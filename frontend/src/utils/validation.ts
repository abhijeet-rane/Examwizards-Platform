export interface ValidationRule {
  required?: boolean;
  minLength?: number;
  maxLength?: number;
  pattern?: RegExp;
  custom?: (value: unknown, formData?: Record<string, unknown>) => string | null;
  message?: string;
}

export interface ValidationRules {
  [field: string]: ValidationRule;
}

export interface ValidationResult {
  isValid: boolean;
  errors: Record<string, string>;
}

export class FormValidator {
  /**
   * Validate a single field
   */
  static validateField(value: unknown, rules: ValidationRule, formData?: Record<string, unknown>): string | null {
    if (rules.required && (value === null || value === undefined || value === '')) {
      return rules.message || 'This field is required';
    }

    if (!rules.required && (value === null || value === undefined || value === '')) {
      return null;
    }

    const stringValue = String(value);

    if (rules.minLength && stringValue.length < rules.minLength) {
      return rules.message || `Minimum length is ${rules.minLength} characters`;
    }

    if (rules.maxLength && stringValue.length > rules.maxLength) {
      return rules.message || `Maximum length is ${rules.maxLength} characters`;
    }

    if (rules.pattern && !rules.pattern.test(stringValue)) {
      return rules.message || 'Invalid format';
    }

    if (rules.custom) {
      const customError = rules.custom(value, formData);
      if (customError) {
        return customError;
      }
    }

    return null;
  }

  /**
   * Validate multiple fields
   */
  static validateForm(data: Record<string, unknown>, rules: ValidationRules): ValidationResult {
    const errors: Record<string, string> = {};

    Object.entries(rules).forEach(([field, rule]) => {
      const error = this.validateField(data[field], rule, data);
      if (error) {
        errors[field] = error;
      }
    });

    return {
      isValid: Object.keys(errors).length === 0,
      errors
    };
  }

  /**
   * Real-time field validation
   */
  static createFieldValidator(rules: ValidationRule) {
    return (value: unknown): string | null => {
      return this.validateField(value, rules);
    };
  }
}

export const ValidationPatterns = {
  email: /^[A-Za-z0-9+_.-]+@([A-Za-z0-9.-]+\.[A-Za-z]{2,})$/,
  phone: /^[+]?[1-9]?[0-9]{7,15}$/,
  url: /^https?:\/\/(www\.)?[-a-zA-Z0-9@:%._+~#=]{1,256}\.[a-zA-Z0-9()]{1,6}\b([-a-zA-Z0-9()@:%_+.~#?&//=]*)$/,
  alphanumeric: /^[a-zA-Z0-9]+$/,
  alphabetic: /^[a-zA-Z]+$/,
  numeric: /^[0-9]+$/,
  decimal: /^\d+(\.\d{1,2})?$/,
  strongPassword: /^(?=.*[a-z])(?=.*[A-Z])(?=.*\d)(?=.*[@$!%*?&])[A-Za-z\d@$!%*?&]{8,}$/
};

export const CommonValidationRules = {
  required: { required: true },

  email: {
    required: true,
    pattern: ValidationPatterns.email,
    message: 'Please enter a valid email address'
  },

  password: {
    required: true,
    minLength: 8,
    message: 'Password must be at least 8 characters long'
  },

  strongPassword: {
    required: true,
    minLength: 8,
    pattern: ValidationPatterns.strongPassword,
    message: 'Password must contain at least 8 characters with uppercase, lowercase, number and special character'
  },

  courseName: {
    required: true,
    minLength: 3,
    maxLength: 100,
    message: 'Course name must be between 3 and 100 characters'
  },

  courseDescription: {
    required: true,
    minLength: 10,
    maxLength: 1000,
    message: 'Description must be between 10 and 1000 characters'
  },

  price: {
    required: true,
    pattern: ValidationPatterns.decimal,
    custom: (value: string) => {
      const num = parseFloat(value);
      if (isNaN(num) || num <= 0) {
        return 'Price must be a positive number';
      }
      if (num > 100000) {
        return 'Price cannot exceed ₹100,000';
      }
      return null;
    }
  },

  phone: {
    pattern: ValidationPatterns.phone,
    message: 'Please enter a valid phone number'
  },

  url: {
    pattern: ValidationPatterns.url,
    message: 'Please enter a valid URL'
  }
};

export const CourseValidationRules = {
  name: CommonValidationRules.courseName,
  description: CommonValidationRules.courseDescription,
  visibility: { required: true },
  pricing: { required: true },
  price: {
    custom: (value: string, formData?: Record<string, unknown>) => {
      if (formData?.pricing === 'PAID') {
        if (!value || value.trim() === '') {
          return 'Price is required for paid courses';
        }
        const num = parseFloat(value);
        if (isNaN(num) || num <= 0) {
          return 'Price must be a positive number';
        }
        if (num > 100000) {
          return 'Price cannot exceed ₹100,000';
        }
      } else if (formData?.pricing === 'FREE' && value && parseFloat(value) > 0) {
        return 'Free courses cannot have a price';
      }
      return null;
    }
  },
  allowedEmails: {
    custom: (value: string, formData?: Record<string, unknown>) => {
      if (formData?.visibility === 'PRIVATE') {
        if (!value || value.trim() === '') {
          return 'Allowed emails are required for private courses';
        }
        const emails = value.split(',').map(email => email.trim());
        for (const email of emails) {
          if (!ValidationPatterns.email.test(email)) {
            return `Invalid email format: ${email}`;
          }
        }
      }
      return null;
    }
  }
};

export const PaymentValidationRules = {
  razorpay_order_id: { required: true, message: 'Order ID is required' },
  razorpay_payment_id: { required: true, message: 'Payment ID is required' },
  razorpay_signature: { required: true, message: 'Payment signature is required' },
  courseId: {
    required: true,
    custom: (value: unknown) => {
      const num = parseInt(String(value));
      if (isNaN(num) || num <= 0) {
        return 'Invalid course ID';
      }
      return null;
    }
  }
};

export const EnrollmentValidationRules = {
  courseId: {
    required: true,
    custom: (value: unknown) => {
      const num = parseInt(String(value));
      if (isNaN(num) || num <= 0) {
        return 'Invalid course ID';
      }
      return null;
    }
  }
};

export const validateEmail = (email: string): boolean => {
  return ValidationPatterns.email.test(email);
};

export const validatePrice = (price: string): boolean => {
  const num = parseFloat(price);
  return !isNaN(num) && num > 0 && num <= 100000;
};

export const validateRequired = (value: unknown): boolean => {
  return value !== null && value !== undefined && value !== '';
};

export const validateLength = (value: string, min: number, max: number): boolean => {
  return value.length >= min && value.length <= max;
};

export default FormValidator;
